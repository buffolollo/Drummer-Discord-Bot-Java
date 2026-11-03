package com.Api;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.utils.Command;
import com.utils.CommandHandler;
import it.buffolollo.Api;
import java.io.IOException;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Enumeration;
import java.util.Map;
import net.dv8tion.jda.api.JDA;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class BotApi {
    private static Logger logger = LogManager.getLogger(BotApi.class);

    private static String getLocalIp() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();

            while (interfaces.hasMoreElements()) {
                NetworkInterface networkInterface = interfaces.nextElement();

                if (!networkInterface.isUp() || networkInterface.isLoopback() || networkInterface.isVirtual()) {
                    continue;
                }

                Enumeration<InetAddress> addresses = networkInterface.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();

                    if (address.isLoopbackAddress() || address.isAnyLocalAddress()) {
                        continue;
                    }

                    String hostAddress = address.getHostAddress();
                    if (hostAddress.contains(":")) {
                        continue;
                    }

                    return hostAddress;
                }
            }
        } catch (SocketException e) {
            logger.error("Unable to detect local IP address", e);
        }

        try {
            return InetAddress.getLocalHost().getHostAddress();
        } catch (Exception e) {
            logger.error("Unable to resolve fallback local IP address", e);
            return "localhost";
        }
    }

    public static void API(JDA client) {
        int port = 8086;

        try {
            Api api = new Api(port, true);

            api.get("/drummer/data", (req, res) -> {
                int servers = client.getGuilds().size();
                long members = client.getGuilds().stream().mapToLong(guild -> guild.getMemberCount()).sum();
                Map<String, Command> cmds = CommandHandler.getCommandsUnique();
                int commands = cmds.size();

                String jsonResponse = String.format(
                        "{\"servers\": %d, \"members\": %d, \"commands\": %d}",
                        servers, members, commands);

                res.send(jsonResponse);
            });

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
                logger.info("⚡️ Server is running at http://" + getLocalIp() + ":" + port);
            });
        } catch (IOException e) {
            logger.error("Failed to start API server", e);
        }
    }
}
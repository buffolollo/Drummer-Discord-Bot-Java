package com.utils;

import redis.clients.jedis.Jedis;

public class Redis {
    public static Jedis jedis;
    public static boolean connected = false;

    public static void connect() {
        try {
            jedis = new Jedis("188.228.194.168", 6428);

            jedis.auth("RootRoot");

            String response = jedis.ping();

            if (!response.equals("PONG")) {
                throw new Exception("Failed to connect to Redis.");
            }

            System.out.println(Color.print("GREEN", "Successfully connected to Redis cache.", true));

            connected = true;
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}

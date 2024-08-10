package com.utils;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

public class YAMLConfig {
    public static Map<String, Object> config;

    public static void load() throws Exception {
        Yaml yaml = new Yaml();

        File configFile = new File("config.yml");

        if (!configFile.exists()) {
            System.out.println(Color.print("RED", "Config not found!"));
            // Copy config.yml from the JAR resources to the desired location
            InputStream in = YAMLConfig.class.getClassLoader().getResourceAsStream("config.yml");

            if (in == null) {
                throw new IllegalStateException("config.yml not found in JAR resources");
            }

            // Copy input stream to the target file
            OutputStream out = Files.newOutputStream(configFile.toPath());
            byte[] buffer = new byte[1024];
            int bytesRead;
            while ((bytesRead = in.read(buffer)) != -1) {
                out.write(buffer, 0, bytesRead);
            }

            in.close();
            out.close();
            System.out.println(Color.print("GREEN", "Config created!"));
        }

        // InputStream in =
        // YAMLConfig.class.getClassLoader().getResourceAsStream("config.yml");

        configFile = new File("config.yml");

        InputStream in = new FileInputStream(configFile);

        Map<String, Object> obj = yaml.load(in);

        config = obj;

        System.out.println(Color.print("GREEN", "Config loaded!"));
        System.out.println(Color.print("GREEN", "Config: cacheDuration = " + config.get("cacheDuration")));
    }
}

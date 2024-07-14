package com.utils;

import java.io.InputStream;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

public class YAMLConfig {
    public static Map<String, Object> config;

    public static void load() throws Exception {
        Yaml yaml = new Yaml();

        InputStream in = YAMLConfig.class.getClassLoader().getResourceAsStream("config.yml");

        if (in == null) {
            throw new IllegalArgumentException("config.yml not found in the classpath");
        }

        Map<String, Object> obj = yaml.load(in);

        config = obj;

        System.out.println(Color.print("GREEN", "Config loaded!"));
    }
}

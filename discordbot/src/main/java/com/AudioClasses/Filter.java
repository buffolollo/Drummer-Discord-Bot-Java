package com.AudioClasses;

public class Filter {
    private String name;
    private String value;
    private String description;
    private boolean needPower;
    private double power;

    public Filter(String name, String value, String description, boolean needPower, double power) {
        this.name = name;
        this.value = value;
        this.description = description;
        this.needPower = needPower;
        this.power = power;
    }

    // Getters

    public String getName() {
        return name;
    }

    public String getValue() {
        return value;
    }

    public String getDescription() {
        return description;
    }

    public boolean isNeedPower() {
        return needPower;
    }

    public double getPower() {
        return power;
    }

    // Setters

    public void setPower(double power) {
        this.power = power;
    }

    // Override toString

    public String toString() {
        return "Filter{" +
                "name='" + name + '\'' +
                ", value='" + value + '\'' +
                ", needPower=" + needPower +
                ", power=" + power +
                '}';
    }
}
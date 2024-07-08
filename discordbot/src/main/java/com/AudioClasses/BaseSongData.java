package com.AudioClasses;

public class BaseSongData {
    private String title, url;

    public BaseSongData(String title, String url) {
        this.title = title;
        this.url = url;
    }

    public String getTitle() {
        return title;
    }

    public String getUrl() {
        return url;
    }
}

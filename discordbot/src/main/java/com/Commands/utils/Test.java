package com.Commands.utils;

import com.utils.Command;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Test implements Command {
    private static boolean running = true;

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        // Create a ByteArrayOutputStream to capture the output
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();

        // Create a PrintStream that wraps the ByteArrayOutputStream
        PrintStream bufferPrintStream = new PrintStream(buffer);

        // Save the original System.out PrintStream
        PrintStream originalOut = System.out;

        // Redirect System.out to the bufferPrintStream
        System.setOut(bufferPrintStream);

        // Start a new thread to continuously read and analyze the output
        Thread captureThread = new Thread(() -> {
            while (running) {
                synchronized (buffer) {
                    if (buffer.size() > 0) {
                        String output = buffer.toString();
                        buffer.reset(); // Clear the buffer

                        // Restore System.out to print the captured output to the console
                        System.setOut(originalOut);
                        System.out.print(output); // Print without adding a new line
                        System.setOut(bufferPrintStream);
                    }
                }

                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });

        captureThread.start();
    }

    @Override
    public boolean needQueue() {
        return false;
    }

    @Override
    public boolean needVoice() {
        return false;
    }

    @Override
    public String getName() {
        return "qwe";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }
}
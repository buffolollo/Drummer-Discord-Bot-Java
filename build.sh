#!/bin/bash
# This script builds the Discord bot and packages it into a JAR file.

cd discordbot
rm ../discordbot.jar
mvn clean package
cp target/discordbot.jar ../discordbot.jar
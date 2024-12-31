#!/bin/bash

cd discordbot
rm ../discordbot.jar
mvn clean package
cp target/discordbot.jar ../discordbot.jar
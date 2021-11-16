FROM adoptopenjdk:11-jre-hotspot
EXPOSE 8080
WORKDIR /var/binarb

COPY /target/binarb-0.0.1.jar binarb.jar

ENTRYPOINT ["java", "-jar", "binarb.jar"]
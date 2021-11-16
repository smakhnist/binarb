FROM adoptopenjdk:11-jre-hotspot

WORKDIR /var/binarb

COPY /target/binarb-0.0.1.jar binarb.jar

ENTRYPOINT ["java", "-jar", "binarb.jar"]
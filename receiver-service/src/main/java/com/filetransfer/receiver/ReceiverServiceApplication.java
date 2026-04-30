package com.filetransfer.receiver;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
@ComponentScan(basePackages = {
    "com.filetransfer.receiver",
    "com.filetransfer.security",
    "com.filetransfer.core"
})
public class ReceiverServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(ReceiverServiceApplication.class, args);
    }
}

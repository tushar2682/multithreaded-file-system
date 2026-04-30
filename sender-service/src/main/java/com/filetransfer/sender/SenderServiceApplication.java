package com.filetransfer.sender;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
@ComponentScan(basePackages = {
    "com.filetransfer.sender",
    "com.filetransfer.security",
    "com.filetransfer.core"
})
public class SenderServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(SenderServiceApplication.class, args);
    }
}

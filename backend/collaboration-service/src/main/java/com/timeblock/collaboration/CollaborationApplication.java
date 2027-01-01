package com.timeblock.collaboration;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients(basePackages = "com.timeblock.collaboration.client")
public class CollaborationApplication {
    public static void main(String[] args) { SpringApplication.run(CollaborationApplication.class, args); }
}

package com.timeblock.repository;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients(basePackages = "com.timeblock.repository.client")
public class RepositoryApplication {
    public static void main(String[] args) { SpringApplication.run(RepositoryApplication.class, args); }
}

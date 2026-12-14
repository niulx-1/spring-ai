package com.spring.agentscope2;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AgentScope2Application {

    public static void main(String[] args) {
        SpringApplication.run(AgentScope2Application.class, args);
    }

}

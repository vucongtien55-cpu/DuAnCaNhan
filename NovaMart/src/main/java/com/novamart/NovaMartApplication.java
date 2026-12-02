package com.novamart;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class NovaMartApplication {

	public static void main(String[] args) {
		SpringApplication.run(NovaMartApplication.class, args);
	}

}

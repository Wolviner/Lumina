package com.Lumina;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@org.springframework.context.annotation.PropertySource("classpath:application-video.properties")
@SpringBootApplication
public class PrototypeApplication {

	public static void main(String[] args) {

		SpringApplication.run(PrototypeApplication.class, args);
		System.out.println("Lumina up and running");
	}

}

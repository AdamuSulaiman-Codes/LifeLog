package com.achlys20.LifeLog;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class LifeLogApplication {

	public static void main(String[] args) {
		SpringApplication.run(LifeLogApplication.class, args);
	}

}

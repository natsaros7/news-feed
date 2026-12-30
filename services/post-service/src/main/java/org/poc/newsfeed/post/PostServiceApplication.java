package org.poc.newsfeed.post;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class PostServiceApplication {

    public static void main(final String[] args) {
        SpringApplication.run(PostServiceApplication.class, args);
    }
}

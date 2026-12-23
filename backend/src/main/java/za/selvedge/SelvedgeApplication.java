package za.selvedge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class SelvedgeApplication {

    public static void main(String[] args) {
        SpringApplication.run(SelvedgeApplication.class, args);
    }
}

package jooyeon;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.TimeZone;

import org.slf4j.LoggerFactory;
import org.slf4j.Logger;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.event.EventListener;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.scheduling.annotation.EnableScheduling;

import jakarta.annotation.PostConstruct;
import jooyeon.application.dart.service.DartApiProperties;
import jooyeon.application.kis.service.KisApiProperties;

@SpringBootApplication
@EnableScheduling
@EnableJpaAuditing
@EnableConfigurationProperties({KisApiProperties.class, DartApiProperties.class})
public class JooyeonApplication {
	private static final Logger log = LoggerFactory.getLogger(JooyeonApplication.class);;
    
	@PostConstruct
	void init() {
		TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
	}

	public static void main(String[] args) {
		SpringApplication.run(JooyeonApplication.class, args);
	}
	
	@EventListener(ApplicationReadyEvent.class)
	public void logTimeAfterReady() {
	    DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS z (XXX)");
	    log.info("Default TimeZone: {}, user.timezone: {}",
	            TimeZone.getDefault().getID(),
	            System.getProperty("user.timezone"));

	    log.info("Now (system default): {}", ZonedDateTime.now().format(fmt));
	    log.info("Now (KST explicit)  : {}", ZonedDateTime.now(ZoneId.of("Asia/Seoul")).format(fmt));
	}

}

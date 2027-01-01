package com.timeblock.auth.service;

import com.timeblock.auth.config.AuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class MailService {
    private static final Logger log = LoggerFactory.getLogger(MailService.class);
    private final ObjectProvider<JavaMailSender> sender;
    private final AuthProperties props;
    private final String host;

    public MailService(ObjectProvider<JavaMailSender> sender, AuthProperties props, @Value("${spring.mail.host:}") String host) {
        this.sender = sender;
        this.props = props;
        this.host = host;
    }

    public void sendLink(String to, String subject, String path, String token) {
        String link = props.frontendUrl() + path + "?token=" + token;
        JavaMailSender mail = sender.getIfAvailable();
        if (mail == null || host.isBlank()) {
            // Local development without SMTP. Disable TIMEBLOCK_LOG_MAIL_LINKS anywhere logs are shared.
            if (props.logMailLinks()) log.info("[local mail] {} for {}: {}", subject, to, link);
            else log.warn("SMTP is not configured; '{}' email was not sent", subject);
            return;
        }
        try {
            var message = new SimpleMailMessage();
            message.setFrom(props.mailFrom());
            message.setTo(to);
            message.setSubject("TimeBlock: " + subject);
            message.setText(link);
            mail.send(message);
        } catch (Exception e) {
            log.warn("Could not send '{}' email: {}", subject, e.getMessage());
        }
    }
}

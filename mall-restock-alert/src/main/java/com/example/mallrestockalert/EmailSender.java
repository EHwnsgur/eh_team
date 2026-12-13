package com.example.mallrestockalert;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * 재입고 알림 이메일 발송.
 * spring.mail.host(환경변수 SPRING_MAIL_HOST)가 설정되어 있으면 실제 메일을 보내고,
 * 없으면 메일 서버 없이 로그만 남기는 모의 발송으로 동작한다.
 * 받는 사람이 이메일 주소가 아니면(예: 휴대폰 번호) 항상 모의 발송으로 기록만 남긴다.
 */
@Slf4j
@Component
public class EmailSender {

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String from;

    public EmailSender(ObjectProvider<JavaMailSender> mailSenderProvider,
                       @Value("${app.mail.from:no-reply@msa-mall.local}") String from) {
        this.mailSenderProvider = mailSenderProvider;
        this.from = from;
    }

    /** @return true = 실제 메일 발송, false = 모의 발송(로그만) */
    public boolean send(String to, String subject, String body) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null || to == null || !EMAIL.matcher(to).matches()) {
            log.info("[EMAIL-SIMULATED] to={} subject={}\n{}", to, subject, body);
            return false;
        }
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(from);
        mail.setTo(to);
        mail.setSubject(subject);
        mail.setText(body);
        sender.send(mail);
        log.info("[EMAIL] sent to={} subject={}", to, subject);
        return true;
    }
}

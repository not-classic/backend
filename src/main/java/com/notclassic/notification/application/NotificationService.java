package com.notclassic.notification.application;

import com.notclassic.content.application.SettingsService;
import com.notclassic.notification.domain.Notification;
import com.notclassic.notification.infrastructure.NotificationRepository;
import com.notclassic.ordering.application.OrderService;
import com.notclassic.ordering.application.OrderService.MailView;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;

/**
 * Envoi des e-mails transactionnels (EF-45) par SMTP (Mailpit en dev, le serveur du client en prod).
 * Chaque envoi est tracé dans notification ; un e-mail déjà parti n'est jamais renvoyé, un échec est réessayé.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notifications;
    private final OrderService orders;
    private final MailComposer composer;
    private final JavaMailSender mailSender;
    private final SettingsService settings;
    private final Clock clock;

    @Value("${notclassic.mail.from:NOT CLASSIC <no-reply@notclassic.local>}")
    private String from;

    /** Envoie (ou renvoie) l'e-mail de ce type pour cette commande, dans sa propre transaction. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendForOrder(Long orderId, Notification.Type type) {
        MailView order = orders.mailView(orderId).orElse(null);
        if (order == null) {
            return;
        }
        String recipient = type == Notification.Type.ADMIN_NEW_ORDER
                ? settings.find("admin.notification.email").filter(s -> !s.isBlank()).orElse(null) : order.email();
        if (recipient == null) {
            return;
        }
        Notification n = notifications.findByOrderIdAndType(orderId, type)
                .orElseGet(() -> notifications.save(new Notification(orderId, type, recipient)));
        if (!n.shouldSend()) {
            return;
        }
        MailComposer.Mail mail = null;
        try {
            mail = composer.compose(type, order);
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            InternetAddress sender = new InternetAddress(from);
            helper.setFrom(sender);
            helper.setTo(recipient);
            helper.setSubject(mail.subject());
            helper.setText(mail.html(), true);
            for (MailComposer.Inline image : mail.images()) {
                helper.addInline(image.contentId(), new ByteArrayResource(image.png()), "image/png");
            }
            mailSender.send(message);
            n.sent(mail.subject(), clock.instant());
            log.info("E-mail {} sent for order {} to {}", type, order.number(), recipient);
        } catch (Exception e) {
            n.failed(mail == null ? null : mail.subject(), e.getClass().getSimpleName() + ": " + e.getMessage());
            log.warn("E-mail {} for order {} failed (attempt {}): {}", type, order.number(), n.getAttempts(), e.getMessage());
        }
    }
}
